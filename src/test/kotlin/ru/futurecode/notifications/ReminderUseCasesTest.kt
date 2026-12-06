package ru.futurecode.notifications

import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import ru.futurecode.data.SqliteStore
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.service.ErrorCode
import ru.futurecode.domain.service.GoalUseCases
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskUseCases

class ReminderUseCasesTest {
    private val now = Instant.parse("2026-12-05T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `T14 reminder appears on threshold and dismissal survives restart and threshold change`(@TempDir directory: Path) = runBlocking {
        val path = directory.resolve("reminders.sqlite3")
        val id = SqliteStore.open(path, clock).use { store ->
            val fixture = fixture(store)
            assertTrue(fixture.reminders.due(now.minusMillis(1)).value().none { it.task.id == fixture.first })
            val pending = fixture.reminders.due(now).value().single { it.task.id == fixture.first }
            assertEquals(now, pending.remindAt)
            assertEquals(pending.id, fixture.reminders.due(now.plusSeconds(5)).value().single { it.task.id == fixture.first }.id)
            fixture.reminders.dismiss(pending.id).value()
            assertTrue(fixture.reminders.due(now).value().none { it.task.id == fixture.first })
            fixture.first
        }
        SqliteStore.open(path, clock).use { reopened ->
            reopened.setSetting(ReminderUseCases.REMINDER_MINUTES, "120")
            val service = ReminderUseCases(reopened, TaskUseCases(reopened, clock), clock)
            assertTrue(service.due(now).value().none { it.task.id == id })
        }
    }

    @Test
    fun `T15 reschedule preserves task content and rejects invalid neighboring deadline`(@TempDir directory: Path) = runBlocking {
        SqliteStore.open(directory.resolve("reminders.sqlite3"), clock).use { store ->
            val fixture = fixture(store)
            val failure = fixture.reminders.reschedule(fixture.first, now.plusSeconds(7200))
            assertEquals(ErrorCode.INVALID_DEADLINE, (failure as Outcome.Failure).code)
            val unchanged = store.read { tasks.find(fixture.first)!! }
            assertEquals(now.plusSeconds(3600), unchanged.deadline)
            val moved = fixture.reminders.reschedule(fixture.first, now.plusSeconds(3700)).value()
            assertEquals("Повторить алгоритмы", moved.title)
            assertEquals("Решить упражнения", moved.description)
            assertTrue(fixture.reminders.due(now).value().none { it.task.id == fixture.first })
            assertEquals(moved.deadline, fixture.reminders.due(now.plusSeconds(100)).value().single { it.task.id == fixture.first }.deadlineSnapshot)
        }
    }

    @Test
    fun `T16 completion from reminder uses ordered completion and active-only filtering`(@TempDir directory: Path) = runBlocking {
        SqliteStore.open(directory.resolve("reminders.sqlite3"), clock).use { store ->
            val fixture = fixture(store)
            val rejected = fixture.reminders.complete(fixture.second)
            assertEquals(ErrorCode.INVALID_SEQUENCE, (rejected as Outcome.Failure).code)
            assertTrue(!store.read { tasks.find(fixture.second)!!.completed })
            fixture.reminders.complete(fixture.first).value()
            assertTrue(fixture.reminders.due(now).value().none { it.task.id == fixture.first })
            GoalUseCases(store, clock).changeStatus(fixture.goal, GoalStatus.CANCELLED).value()
            assertTrue(fixture.reminders.due(now.plusSeconds(3600)).value().none { it.task.goalId == fixture.goal })
        }
    }

    private suspend fun fixture(store: SqliteStore): Fixture {
        val goals = GoalUseCases(store, clock)
        val tasks = TaskUseCases(store, clock)
        val goal = goals.create(GoalDraft("Подготовиться к экзамену", "", now.plusSeconds(10800))).value()
        goals.changeStatus(goal.id, GoalStatus.ACTIVE).value()
        val first = tasks.create(goal.id, TaskDraft("Повторить алгоритмы", "Решить упражнения", now.plusSeconds(3600))).value()
        val second = tasks.create(goal.id, TaskDraft("Пробный экзамен", "", now.plusSeconds(7200))).value()
        return Fixture(goal.id, first.id, second.id, ReminderUseCases(store, tasks, clock))
    }

    private data class Fixture(val goal: Long, val first: Long, val second: Long, val reminders: ReminderUseCases)

    private fun <T> Outcome<T>.value(): T = when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> error("$code: $message")
    }
}
