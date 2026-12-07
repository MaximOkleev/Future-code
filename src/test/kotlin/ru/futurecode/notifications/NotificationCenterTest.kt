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
            assertEquals(now.plusSeconds(120 - 3600), renewed.remindAt)
            assertEquals(ReminderState.RESCHEDULED, service.center(now).value().single { it.reminder.id == old.id }.state)
        }
    }

    @Test
    fun `migration preserves user task and closed reminders from version one`(@TempDir dir: Path) = runBlocking {
        verifyLegacyMigration(dir.resolve("migration.sqlite3"), 1)
    }

    @Test
    fun `version two database migrates reminder generations without losing dismissal`(@TempDir dir: Path) = runBlocking {
        verifyLegacyMigration(dir.resolve("version-two.sqlite3"), 2)
    }

    @Test
    fun `version three deduplicates legacy threshold rows and preserves canonical dismissal`(@TempDir dir: Path) = runBlocking {
        verifyLegacyMigration(dir.resolve("version-three.sqlite3"), 3)
    }

    private suspend fun verifyLegacyMigration(path: Path, version: Int) {
        val taskId = SqliteStore.open(path, clock).use { store ->
            val task = createTask(store, now.plusSeconds(120))
            val service = service(store)
            service.dismiss(service.due(now).value().single { it.task.id == task }.id).value()
            task
        }
        DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
            connection.autoCommit = false
            connection.createStatement().use { statement ->
                val extra = (if (version >= 2) ", snoozed_until INTEGER" else "") + (if (version == 3) ", generation INTEGER NOT NULL DEFAULT 0" else "")
                val columns = "id,task_id,deadline_snapshot,remind_at,dismissed_at" + (if (version >= 2) ",snoozed_until" else "") + (if (version == 3) ",generation" else "")
                statement.execute("CREATE TABLE old_reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE, deadline_snapshot INTEGER NOT NULL, remind_at INTEGER NOT NULL, dismissed_at INTEGER $extra, UNIQUE(task_id,deadline_snapshot,remind_at))")
                statement.execute("INSERT INTO old_reminders ($columns) SELECT $columns FROM reminders")
                statement.execute("DROP TABLE reminders")
                statement.execute("ALTER TABLE old_reminders RENAME TO reminders")
                if (version < 3) {
                    statement.execute("DROP TRIGGER task_deadline_reminder_generation")
                    statement.execute("ALTER TABLE tasks DROP COLUMN reminder_generation")
                } else {
                    statement.execute("INSERT INTO reminders(task_id,deadline_snapshot,remind_at,generation) SELECT task_id,deadline_snapshot,remind_at-60000,generation FROM reminders WHERE task_id=$taskId")
                }
                statement.executeUpdate("UPDATE settings SET value='$version' WHERE key='schema_version'")
            }
            connection.commit()
        }
        SqliteStore.open(path, clock).use { store ->
            assertEquals("4", store.setting("schema_version"))
            assertEquals("Мой этап", store.read { tasks.find(taskId)?.title })
            val entry = service(store).center(now).value().single { it.reminder.task.id == taskId }
            assertEquals(ReminderState.DISMISSED, entry.state)
            assertTrue(entry.snoozedUntil == null)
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
