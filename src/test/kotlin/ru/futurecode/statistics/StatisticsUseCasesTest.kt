package ru.futurecode.statistics

import java.time.Instant
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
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
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.StatisticsUseCases

class StatisticsUseCasesTest {
    private val now = Instant.parse("2026-12-06T10:00:00Z")

    @Test
    fun `T13 report contains only active groups with ordered stages current task and rounded progress`() = runBlocking {
        val allGoals = GoalStatus.entries.mapIndexed { index, status ->
            Goal(index.toLong() + 1, status.name, "", now.plusSeconds(100), status, now)
        } + Goal(5, "Пустая активная цель", "", now.plusSeconds(200), GoalStatus.ACTIVE, now)
        val active = allGoals.single { it.id == 2L }
        val stages = List(8) { index ->
            Task(
                id = index.toLong() + 1,
                goalId = active.id,
                title = "Этап ${index + 1}",
                description = "",
                deadline = now.plusSeconds(index.toLong()),
                position = index + 1,
                completed = index < 7,
                completedAt = now.takeIf { index < 7 },
            )
        }
        val store = ReportStore(allGoals, stages.reversed())
        val service = StatisticsUseCases(store)
        val groups = service.report().value()
        assertEquals(listOf(2L, 5L), groups.map { it.goal.id })
        assertEquals(stages, groups.first().tasks)
        assertEquals(88, groups.first().progress)
        assertEquals(8L, groups.first().currentTaskId)
        assertEquals(0, groups.last().progress)
        assertNull(groups.last().currentTaskId)
        assertEquals(groups.take(1), service.report(active.id).value())
        assertEquals(emptyList<Any>(), service.report(999).value())
        assertEquals(emptyList<Any>(), service.report(1).value())
        assertEquals(4, store.reads)
    }

    @Test
    fun `report does not designate a current task when all stages are completed`() = runBlocking {
        val goal = Goal(1, "Цель", "", now, GoalStatus.ACTIVE, now)
        val task = Task(1, goal.id, "Этап", "", now, 1, completed = true, completedAt = now)
        val report = StatisticsUseCases(ReportStore(listOf(goal), listOf(task))).report().value().single()
        assertEquals(100, report.progress)
        assertNull(report.currentTaskId)
    }

    private fun <T> Outcome<T>.value(): T = when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> error("$code: $message")
    }
}

private class ReportStore(
    private val goalRows: List<Goal>,
    private val taskRows: List<Task>,
) : UnitOfWork {
    var reads = 0
    override val changes = emptyFlow<Unit>()

    private val repositories = object : RepositoryTransaction {
        override val goals = object : GoalRepository {
            override fun list() = goalRows
            override fun find(id: Long) = goalRows.find { it.id == id }
            override fun insert(draft: GoalDraft, createdAt: Instant, status: GoalStatus): Goal = error("Read only")
            override fun update(goal: Goal) = error("Read only")
            override fun delete(id: Long) = error("Read only")
        }
        override val tasks = object : TaskRepository {
            override fun list(goalId: Long) = taskRows.filter { it.goalId == goalId }
            override fun find(id: Long) = taskRows.find { it.id == id }
            override fun insert(goalId: Long, draft: TaskDraft, position: Int): Task = error("Read only")
            override fun update(task: Task) = error("Read only")
            override fun delete(id: Long) = error("Read only")
        }
    }

    override suspend fun <T> read(block: RepositoryTransaction.() -> T): T {
        reads++
        return repositories.block()
    }

    override suspend fun <T> write(block: RepositoryTransaction.() -> T): T = error("Read only")
}
