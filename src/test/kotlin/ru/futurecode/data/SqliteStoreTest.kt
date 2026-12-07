package ru.futurecode.data

import java.nio.file.Path
import java.sql.DriverManager
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.TaskDraft

class SqliteStoreTest {
    @TempDir
    lateinit var directory: Path

    private val clock = Clock.fixed(Instant.parse("2026-12-05T06:42:00Z"), ZoneId.of("Europe/Moscow"))
    private val deadline = Instant.parse("2027-01-08T17:30:00Z")
    private val path get() = directory.resolve("test.sqlite3")

    @Test
    fun `first open creates planned demo data and reopening keeps user changes`() = runBlocking {
        val savedGoal = SqliteStore.open(path, clock).use { store ->
            assertEquals("4", store.setting(SCHEMA_VERSION))
            val demo = store.read { goals.list().associateWith { tasks.list(it.id) } }
            val expected = mapOf(
                "Создать портфолио" to Triple(GoalStatus.COMPLETED, 4, 4),
                "Подготовиться к экзамену" to Triple(GoalStatus.ACTIVE, 1, 6),
                "Английский B1" to Triple(GoalStatus.ACTIVE, 3, 6),
                "Создать мобильное приложение" to Triple(GoalStatus.ACTIVE, 7, 8),
                "Освоить графический дизайн" to Triple(GoalStatus.CANCELLED, 0, 5),
            )
            assertEquals(expected, demo.map { (goal, steps) ->
                goal.title to Triple(goal.status, steps.count { it.completed }, steps.size)
            }.toMap())
            for ((goal, steps) in demo) {
                assertEquals(steps.last().deadline, goal.deadline)
                assertTrue(goal.description.isNotBlank())
                assertTrue(steps.zipWithNext().all { (first, next) -> first.deadline < next.deadline })
                assertTrue(steps.all {
                    it.description.isNotBlank() && it.deadline.atZone(clock.zone).toLocalTime() == LocalTime.of(18, 0)
                })
                assertTrue(steps.filter { it.completed }.all { it.completedAt != null && it.completedAt <= clock.instant() })
            }
            val first = demo.keys.first()
            store.write {
                goals.delete(first.id)
                goals.insert(GoalDraft("Своё дело", "Текст\nс переносом", deadline), clock.instant()).also {
                    tasks.insert(it.id, TaskDraft("Первый этап", "Описание этапа", deadline), 1)
                }
            }
        }

        SqliteStore.open(path, clock).use { reopened ->
            assertEquals(savedGoal, reopened.read { goals.find(savedGoal.id) })
            assertEquals(listOf("Первый этап"), reopened.read { tasks.list(savedGoal.id).map { it.title } })
            assertEquals(5, reopened.read { goals.list().size })
            reopened.write { goals.list().forEach { goals.delete(it.id) } }
        }

        SqliteStore.open(path, clock).use { reopened ->
            assertTrue(reopened.read { goals.list().isEmpty() })
        }
    }

    @Test
    fun `failed transaction rolls back without publishing a change`() = runBlocking {
        SqliteStore.open(path, clock).use { store ->
            val signal = async(start = CoroutineStart.UNDISPATCHED) { store.changes.first() }
            val initial = store.read { goals.list() }
            val failure = runCatching {
                store.write {
                    val goal = goals.insert(GoalDraft("Временная цель", "", deadline), clock.instant())
                    tasks.insert(goal.id, TaskDraft("Временный этап", "", deadline), 1)
                    error("Test rollback")
                }
            }.exceptionOrNull()
            assertEquals("Test rollback", failure?.message)
            assertEquals(initial, store.read { goals.list() })
            assertFalse(signal.isCompleted)
            store.setSetting("test_setting", "checked")
            withTimeout(1_000) { signal.await() }
            assertEquals("checked", store.setting("test_setting"))
        }
    }

    @Test
    fun `foreign keys isolate tasks and delete related reminders transitively`() = runBlocking {
        SqliteStore.open(path, clock).use { store ->
            val entries = store.write {
                listOf("Цель A", "Цель B").map { title ->
                    val goal = goals.insert(GoalDraft(title, "", deadline), clock.instant())
                    val task = tasks.insert(goal.id, TaskDraft("Этап $title", "", deadline), 1)
                    goal to task
                }
            }
            for ((goal, task) in entries) {
                assertEquals(listOf(task), store.read { tasks.list(goal.id) })
            }
            val (deletedGoal, deletedTask) = entries.first()
            val (retainedGoal, retainedTask) = entries.last()
            DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
                connection.prepareStatement(
                    "INSERT INTO reminders (task_id, deadline_snapshot, remind_at) VALUES (?, ?, ?)",
                ).use { statement ->
                    statement.setLong(1, deletedTask.id)
                    statement.setLong(2, deadline.toEpochMilli())
                    statement.setLong(3, deadline.toEpochMilli())
                    statement.executeUpdate()
                }
            }
            store.write { goals.delete(deletedGoal.id) }
            assertTrue(store.read { tasks.list(deletedGoal.id).isEmpty() })
            assertEquals(listOf(retainedTask), store.read { tasks.list(retainedGoal.id) })
            DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT count(*) FROM reminders").use {
                        assertTrue(it.next())
                        assertEquals(0, it.getInt(1))
                    }
                }
            }
            assertTrue(runCatching {
                store.write { tasks.insert(deletedGoal.id, TaskDraft("Этап без цели", "", deadline), 1) }
            }.isFailure)
            assertTrue(runCatching {
                store.read { goals.insert(GoalDraft("Запись в чтении", "", deadline), clock.instant()) }
            }.isFailure)
        }
    }

    @Test
    fun `concurrent stores initialize once and serialize read modify write`() = runBlocking {
        val stores = List(2) { async { SqliteStore.open(path, clock) } }.awaitAll()
        try {
            assertEquals(5, stores.first().read { goals.list().size })
            val goal = stores.first().write { goals.insert(GoalDraft("Новая цель", "", deadline), clock.instant()) }
            stores.mapIndexed { index, store ->
                async {
                    store.write {
                        val next = (tasks.list(goal.id).maxOfOrNull { it.position } ?: 0) + 1
                        tasks.insert(goal.id, TaskDraft("Этап ${index + 1}", "", deadline), next)
                    }
                }
            }.awaitAll()
            assertEquals(listOf(1, 2), stores.last().read { tasks.list(goal.id).map { it.position } })
        } finally {
            stores.forEach(SqliteStore::close)
        }
    }
}
