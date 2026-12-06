package ru.futurecode.domain

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.repository.GoalRepository
import ru.futurecode.domain.repository.RepositoryTransaction
import ru.futurecode.domain.repository.TaskRepository
import ru.futurecode.domain.repository.UnitOfWork
import ru.futurecode.domain.service.ErrorCode
import ru.futurecode.domain.service.GoalUseCases
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskUseCases
import ru.futurecode.domain.service.progressPercent

class DomainUseCasesTest {
    private val now = Instant.parse("2026-12-05T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val store = MemoryStore()
    private val goals = GoalUseCases(store, clock)
    private val tasks = TaskUseCases(store, clock)

    @Test
    fun `T01 through T04 enforce both neighbors and the goal deadline`() = runBlocking {
        val goal = createActiveGoal()
        val first = tasks.create(goal.id, draft(10)).value()
        assertRejected(ErrorCode.INVALID_DEADLINE, tasks.create(goal.id, draft(10)))
        assertRejected(ErrorCode.INVALID_DEADLINE, tasks.create(goal.id, draft(9)))
        assertRejected(ErrorCode.INVALID_DEADLINE, tasks.create(goal.id, draft(101)))
        val middle = tasks.create(goal.id, draft(50)).value()
        val last = tasks.create(goal.id, draft(100)).value()
        assertRejected(ErrorCode.INVALID_DEADLINE, tasks.update(middle.id, draft(101)))
        assertRejected(ErrorCode.INVALID_DEADLINE, tasks.update(middle.id, draft(100)))
        assertRejected(ErrorCode.INVALID_DEADLINE, tasks.update(middle.id, draft(10)))
        assertRejected(ErrorCode.INVALID_DEADLINE, goals.update(goal.id, GoalDraft("Цель", "", now.plusMillis(99))))
        assertEquals(listOf(first, middle, last), tasks.list(goal.id).value())
        assertEquals(goal.deadline, goals.get(goal.id).value().goal.deadline)
    }

    @Test
    fun `T05 through T07 enforce ordered completion and reopen a completed goal`() = runBlocking {
        val goal = createActiveGoal()
        val first = tasks.create(goal.id, draft(10)).value()
        val second = tasks.create(goal.id, draft(20)).value()
        assertRejected(ErrorCode.INVALID_SEQUENCE, tasks.setCompleted(second.id, true))
        assertFalse(tasks.setCompleted(first.id, true).value().goalJustCompleted)
        val completed = tasks.setCompleted(second.id, true).value()
        assertTrue(completed.goalJustCompleted)
        assertEquals(GoalStatus.COMPLETED, completed.goalStatus)
        assertEquals(now, goals.get(goal.id).value().goal.completedAt)
        assertFalse(tasks.setCompleted(second.id, true).value().goalJustCompleted)
        assertRejected(ErrorCode.INVALID_SEQUENCE, tasks.setCompleted(first.id, false))
        assertRejected(ErrorCode.INVALID_STATUS, tasks.delete(second.id))
        val opened = goals.changeStatus(goal.id, GoalStatus.ACTIVE).value()
        assertEquals(50, opened.progress)
        assertFalse(opened.tasks.last().completed)
        assertTrue(tasks.setCompleted(second.id, true).value().goalJustCompleted)
        assertEquals(GoalStatus.ACTIVE, tasks.setCompleted(second.id, false).value().goalStatus)
    }

    @Test
    fun `T08 rounds the documented progress scenarios`() {
        for ((complete, total, expected) in listOf(
            Triple(0, 0, 0), Triple(1, 6, 17), Triple(3, 6, 50), Triple(7, 8, 88), Triple(4, 4, 100),
        )) {
            val stages = List(total) { Task(it.toLong(), 1, "Этап", "", now, it, completed = it < complete) }
            assertEquals(expected, progressPercent(stages))
        }
    }

    @Test
    fun `T09 copies independent tasks and shifts both deadlines`() = runBlocking {
        val goal = createActiveGoal()
        val first = tasks.create(goal.id, draft(10)).value()
        tasks.create(goal.id, draft(20)).value()
        tasks.setCompleted(first.id, true).value()
        val copied = goals.copy(goal.id, goal.deadline.plusSeconds(60)).value()
        assertEquals(GoalStatus.CREATED, copied.goal.status)
        assertEquals(0, copied.progress)
        assertEquals(listOf(now.plusSeconds(60).plusMillis(10), now.plusSeconds(60).plusMillis(20)), copied.tasks.map { it.deadline })
        assertTrue(copied.tasks.none { it.id == first.id || it.goalId == goal.id || it.completed })
        assertEquals(50, goals.get(goal.id).value().progress)
    }

    @Test
    fun `T17 competing inserts cannot both claim the same next deadline`() = runBlocking {
        val goal = createActiveGoal()
        val results = List(2) { async { tasks.create(goal.id, draft(10)) } }.awaitAll()
        assertEquals(1, results.count { it is Outcome.Success })
        assertEquals(1, results.count { it is Outcome.Failure && it.code == ErrorCode.INVALID_DEADLINE })
        assertEquals(1, tasks.list(goal.id).value().size)
    }

    @Test
    fun `cancellation prevents mutation until explicit restoration`() = runBlocking {
        val goal = createActiveGoal()
        val first = tasks.create(goal.id, draft(10)).value()
        goals.changeStatus(goal.id, GoalStatus.CANCELLED).value()
        assertRejected(ErrorCode.INVALID_STATUS, tasks.update(first.id, draft(20)))
        assertRejected(ErrorCode.INVALID_STATUS, goals.delete(goal.id))
        assertEquals(GoalStatus.ACTIVE, goals.changeStatus(goal.id, GoalStatus.ACTIVE).value().goal.status)
        assertEquals(first.id, tasks.update(first.id, draft(20)).value().id)
    }

    @Test
    fun `deleting the only stage leaves an active goal at zero percent`() = runBlocking {
        val goal = createActiveGoal()
        val stage = tasks.create(goal.id, draft(10)).value()
        tasks.delete(stage.id).value()
        val details = goals.get(goal.id).value()
        assertEquals(0, details.progress)
        assertEquals(GoalStatus.ACTIVE, details.goal.status)
    }

    private fun draft(offset: Long) = TaskDraft("Этап $offset", "", now.plusMillis(offset))

    private suspend fun createActiveGoal(): Goal {
        val goal = goals.create(GoalDraft("Цель", "", now.plusMillis(100))).value()
        return goals.changeStatus(goal.id, GoalStatus.ACTIVE).value().goal
    }

    private fun <T> Outcome<T>.value(): T = when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> error("$code: $message")
    }

    private fun assertRejected(code: ErrorCode, result: Outcome<*>) =
        assertEquals(code, (result as? Outcome.Failure)?.code)
}

private class MemoryStore : UnitOfWork {
    private val mutex = Mutex()
    private var goalRows = linkedMapOf<Long, Goal>()
    private var taskRows = linkedMapOf<Long, Task>()
    private var nextGoal = 1L
    private var nextTask = 1L
    override val changes = emptyFlow<Unit>()

    private val repositories = object : RepositoryTransaction {
        override val goals = object : GoalRepository {
            override fun list() = goalRows.values.toList()
            override fun find(id: Long) = goalRows[id]
            override fun insert(draft: GoalDraft, createdAt: Instant, status: GoalStatus) =
                Goal(nextGoal++, draft.title, draft.description, draft.deadline, status, createdAt).also(::update)
            override fun update(goal: Goal) { goalRows[goal.id] = goal }
            override fun delete(id: Long) {
                goalRows.remove(id)
                taskRows.values.removeAll { it.goalId == id }
            }
        }
        override val tasks = object : TaskRepository {
            override fun list(goalId: Long) = taskRows.values.filter { it.goalId == goalId }.sortedBy(Task::position)
            override fun find(id: Long) = taskRows[id]
            override fun insert(goalId: Long, draft: TaskDraft, position: Int) =
                Task(nextTask++, goalId, draft.title, draft.description, draft.deadline, position).also(::update)
            override fun update(task: Task) { taskRows[task.id] = task }
            override fun delete(id: Long) { taskRows.remove(id) }
        }
    }

    override suspend fun <T> read(block: RepositoryTransaction.() -> T): T = mutex.withLock { repositories.block() }
    override suspend fun <T> write(block: RepositoryTransaction.() -> T): T = mutex.withLock {
        val goalsBefore = LinkedHashMap(goalRows)
        val tasksBefore = LinkedHashMap(taskRows)
        try {
            repositories.block()
        } catch (failure: Throwable) {
            goalRows = goalsBefore
            taskRows = tasksBefore
            throw failure
        }
    }
}
