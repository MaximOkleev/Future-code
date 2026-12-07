package ru.futurecode.notifications

import java.nio.file.Path
import java.sql.DriverManager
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
import ru.futurecode.domain.service.GoalUseCases
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskUseCases

class NotificationCenterTest {
    private val now = Instant.parse("2026-12-07T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `overdue task appears after app starts and stays dismissed after reopening`(@TempDir dir: Path) = runBlocking {
        val path = dir.resolve("overdue.sqlite3")
        val id = SqliteStore.open(path, clock).use { store ->
            val task = createTask(store, now.minusSeconds(600))
            val service = service(store)
            val reminder = service.due(now).value().single { it.task.id == task }
            assertEquals(reminder.id, service.due(now.plusSeconds(60)).value().single { it.task.id == task }.id)
            service.dismiss(reminder.id).value()
            task
        }
        SqliteStore.open(path, clock).use { store ->
            val service = service(store)
            assertTrue(service.due(now.plusSeconds(60)).value().none { it.task.id == id })
            assertEquals(ReminderState.DISMISSED, service.center(now).value().single { it.reminder.task.id == id }.state)
        }
    }

    @Test
    fun `snooze survives restart and becomes pending at exact boundary`(@TempDir dir: Path) = runBlocking {
        val path = dir.resolve("snooze.sqlite3")
        val id = SqliteStore.open(path, clock).use { store ->
            val task = createTask(store, now.plusSeconds(120))
            val service = service(store)
            val reminder = service.due(now).value().single { it.task.id == task }
            service.snooze(reminder.id, 5).value()
            assertEquals(ReminderState.SNOOZED, service.center(now).value().single { it.reminder.id == reminder.id }.state)
            assertTrue(service.due(now.plusSeconds(299)).value().none { it.id == reminder.id })
            reminder.id
        }
        SqliteStore.open(path, clock).use { store ->
            val service = service(store)
            assertTrue(service.due(now.plusSeconds(299)).value().none { it.id == id })
            assertEquals(id, service.due(now.plusSeconds(300)).value().single { it.id == id }.id)
            assertTrue(service.snooze(id, 7) is Outcome.Failure)
        }
    }

    @Test
    fun `rescheduling retains old entry and creates new reminder without old snooze`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("moved.sqlite3"), clock).use { store ->
            val task = createTask(store, now.plusSeconds(120))
            val service = service(store)
            val old = service.due(now).value().single { it.task.id == task }
            service.snooze(old.id, 15).value()
            service.reschedule(task, now.plusSeconds(600)).value()
            val entries = service.center(now).value().filter { it.reminder.task.id == task }
            assertEquals(2, entries.size)
            assertEquals(ReminderState.RESCHEDULED, entries.single { it.reminder.id == old.id }.state)
            assertEquals(ReminderState.PENDING, entries.single { it.reminder.id != old.id }.state)
            assertTrue(service.snooze(old.id, 5) is Outcome.Failure)
            service.complete(task).value()
            assertTrue(service.due(now).value().none { it.task.id == task })
        }
    }

    @Test
    fun `dismissed reminder is renewed when deadline returns to original value`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("returned.sqlite3"), clock).use { store ->
            val task = createTask(store, now.plusSeconds(120))
            val service = service(store)
            val old = service.due(now).value().single { it.task.id == task }
            service.dismiss(old.id).value()
            service.reschedule(task, now.plusSeconds(180)).value()
            service.reschedule(task, now.plusSeconds(120)).value()
            val renewed = service.due(now).value().single { it.task.id == task }
            assertTrue(renewed.id != old.id)
            assertEquals(ReminderState.RESCHEDULED, service.center(now).value().single { it.reminder.id == old.id }.state)
        }
    }

    @Test
    fun `migration preserves user task and closed reminders from version one`(@TempDir dir: Path) = runBlocking {
        val path = dir.resolve("migration.sqlite3")
        val taskId = SqliteStore.open(path, clock).use { store ->
            val task = createTask(store, now.plusSeconds(120))
            val service = service(store)
            service.dismiss(service.due(now).value().single { it.task.id == task }.id).value()
            task
        }
        DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
            connection.autoCommit = false
            connection.createStatement().use { statement ->
                statement.execute("DROP TRIGGER task_deadline_reminder_generation")
                statement.execute("ALTER TABLE reminders DROP COLUMN generation")
                statement.execute("ALTER TABLE reminders DROP COLUMN snoozed_until")
                statement.execute("ALTER TABLE tasks DROP COLUMN reminder_generation")
                statement.executeUpdate("UPDATE settings SET value='1' WHERE key='schema_version'")
            }
            connection.commit()
        }
        SqliteStore.open(path, clock).use { store ->
            assertEquals("3", store.setting("schema_version"))
            assertEquals("Мой этап", store.read { tasks.find(taskId)?.title })
            val entry = service(store).center(now).value().single { it.reminder.task.id == taskId }
            assertEquals(ReminderState.DISMISSED, entry.state)
            assertTrue(entry.snoozedUntil == null)
        }
    }

    @Test
    fun `version two database migrates reminder generations without losing dismissal`(@TempDir dir: Path) = runBlocking {
        val path = dir.resolve("version-two.sqlite3")
        val taskId = SqliteStore.open(path, clock).use { store ->
            val task = createTask(store, now.plusSeconds(120))
            val service = service(store)
            service.dismiss(service.due(now).value().single { it.task.id == task }.id).value()
            task
        }
        DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("DROP TRIGGER task_deadline_reminder_generation")
                statement.execute("ALTER TABLE reminders DROP COLUMN generation")
                statement.execute("ALTER TABLE tasks DROP COLUMN reminder_generation")
                statement.executeUpdate("UPDATE settings SET value='2' WHERE key='schema_version'")
            }
        }
        SqliteStore.open(path, clock).use { store ->
            assertEquals("3", store.setting("schema_version"))
            assertEquals(ReminderState.DISMISSED, service(store).center(now).value().single { it.reminder.task.id == taskId }.state)
        }
    }

    private fun service(store: SqliteStore) = ReminderUseCases(store, TaskUseCases(store, clock), clock)

    private suspend fun createTask(store: SqliteStore, deadline: Instant): Long {
        val goals = GoalUseCases(store, clock)
        val tasks = TaskUseCases(store, clock)
        val goal = goals.create(GoalDraft("Моя цель", "", now.plusSeconds(7200))).value()
        goals.changeStatus(goal.id, GoalStatus.ACTIVE).value()
        return tasks.create(goal.id, TaskDraft("Мой этап", "", deadline)).value().id
    }

    private fun <T> Outcome<T>.value(): T = when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> error("$code: $message")
    }
}
