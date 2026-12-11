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
import ru.futurecode.domain.service.TaskService

class ReminderUseCasesTest {
    private val now = Instant.parse("2026-12-05T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `reschedule retains a concurrent rename at the domain boundary`(@TempDir directory: Path) = runBlocking {
        SqliteStore.open(directory.resolve("concurrent.sqlite3"), clock).use { store ->
            val fixture = fixture(store)
            val base = TaskUseCases(store, clock)
            suspend fun rename() {
                store.write {
                    val latest = tasks.find(fixture.first)!!
                    tasks.update(latest.copy(title = "Новое название", description = "Новые детали"))
                }
            }
            val interleaved = object : TaskService by base {
                override suspend fun update(id: Long, draft: TaskDraft): Outcome<ru.futurecode.domain.model.Task> {
                    rename()
                    return base.update(id, draft)
                }
                override suspend fun reschedule(id: Long, deadline: Instant): Outcome<ru.futurecode.domain.model.Task> {
                    rename()
                    return base.reschedule(id, deadline)
                }
            }
            val service = ReminderUseCases(store, interleaved, clock)
            val moved = service.reschedule(fixture.first, now.plusSeconds(3720)).value()
            assertEquals("Новое название", moved.title)
            assertEquals("Новые детали", moved.description)
            assertEquals(now.plusSeconds(3720), moved.deadline)
        }
    }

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
            val moved = fixture.reminders.reschedule(fixture.first, now.plusSeconds(3720)).value()
            assertEquals("Повторить алгоритмы", moved.title)
            assertEquals("Решить упражнения", moved.description)
            assertTrue(fixture.reminders.due(now).value().none { it.task.id == fixture.first })
            assertEquals(moved.deadline, fixture.reminders.due(now.plusSeconds(120)).value().single { it.task.id == fixture.first }.deadlineSnapshot)
        }
    }

    @Test
    fun `T16 completion from reminder uses ordered completion and cancelled-goal filtering`(@TempDir directory: Path) = runBlocking {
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

    @Test
    fun `created goal receives reminders and snooze survives until activation and completion`(@TempDir directory: Path) = runBlocking {
        val path = directory.resolve("created.sqlite3")
        val ids = SqliteStore.open(path, clock).use { store ->
            val goals = GoalUseCases(store, clock)
            val tasks = TaskUseCases(store, clock)
            val service = ReminderUseCases(store, tasks, clock)
            val goal = goals.create(GoalDraft("Созданная цель", "", now.plusSeconds(10800))).value()
            val first = tasks.create(goal.id, TaskDraft("Первый", "", now.plusSeconds(3600))).value()
            val second = tasks.create(goal.id, TaskDraft("Второй", "", now.plusSeconds(7200))).value()
            val pending = service.due(now).value().single { it.task.id == first.id }
            service.snooze(pending.id, 5).value()
            assertTrue(service.due(now.plusSeconds(299)).value().none { it.id == pending.id })
            assertEquals(GoalStatus.CREATED, goals.get(goal.id).value().goal.status)
            Triple(goal.id, first.id, second.id)
        }
        SqliteStore.open(path, clock).use { store ->
            val goals = GoalUseCases(store, clock)
            val service = ReminderUseCases(store, TaskUseCases(store, clock), clock)
            assertTrue(service.due(now.plusSeconds(300)).value().any { it.task.id == ids.second })
            assertEquals(ErrorCode.INVALID_SEQUENCE, (service.complete(ids.third) as Outcome.Failure).code)
            assertEquals(GoalStatus.CREATED, goals.get(ids.first).value().goal.status)
            assertEquals(GoalStatus.ACTIVE, service.complete(ids.second).value().goalStatus)
            assertTrue(service.complete(ids.third).value().goalJustCompleted)
            assertEquals(GoalStatus.COMPLETED, goals.get(ids.first).value().goal.status)
            assertTrue(service.due(now.plusSeconds(7200)).value().none { it.task.goalId == ids.first })
        }
    }

    @Test
    fun `created reminder can be moved and dismissed while cancelled reminders stay inactive`(@TempDir directory: Path) = runBlocking {
        SqliteStore.open(directory.resolve("created-actions.sqlite3"), clock).use { store ->
            val goals = GoalUseCases(store, clock)
            val tasks = TaskUseCases(store, clock)
            val service = ReminderUseCases(store, tasks, clock)
            val goal = goals.create(GoalDraft("Созданная цель", "", now.plusSeconds(7200))).value()
            val task = tasks.create(goal.id, TaskDraft("Этап", "", now.plusSeconds(3600))).value()
            val original = service.due(now).value().single { it.task.id == task.id }
            service.reschedule(task.id, now.plusSeconds(3660)).value()
            assertTrue(service.due(now).value().none { it.task.id == task.id })
            val renewed = service.due(now.plusSeconds(60)).value().single { it.task.id == task.id }
            assertTrue(original.id != renewed.id)
            service.dismiss(renewed.id).value()
            assertTrue(service.due(now.plusSeconds(120)).value().none { it.task.id == task.id })
            goals.changeStatus(goal.id, GoalStatus.CANCELLED).value()
            assertEquals(ErrorCode.INVALID_STATUS, (service.reschedule(task.id, now.plusSeconds(3720)) as Outcome.Failure).code)
            assertTrue(service.due(now.plusSeconds(600)).value().none { it.task.id == task.id })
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
