package ru.futurecode.data

import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.service.ErrorCode
import ru.futurecode.domain.service.GoalUseCases
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.TaskUseCases

class GoalFormStatusTest {
    private val now = Instant.parse("2026-12-11T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val draft = GoalDraft("Тестовая цель", "Описание", now.plusSeconds(600))

    @Test
    fun `creation saves selected status and rejects empty completed goal`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("test.sqlite3"), clock).use { store ->
            val goals = GoalUseCases(store, clock)
            for (status in listOf(GoalStatus.CREATED, GoalStatus.ACTIVE, GoalStatus.CANCELLED)) {
                val created = goals.create(draft, status).value()
                assertEquals(status, goals.get(created.id).value().goal.status)
            }
            val before = goals.list().value()
            val result = goals.create(draft, GoalStatus.COMPLETED)
            assertEquals(ErrorCode.INVALID_STATUS, (result as? Outcome.Failure)?.code)
            assertEquals(before, goals.list().value())
        }
    }

    @Test
    fun `editing saves title deadline and status together across restart`(@TempDir dir: Path) = runBlocking {
        val path = dir.resolve("test.sqlite3")
        val edited = SqliteStore.open(path, clock).use { store ->
            val goals = GoalUseCases(store, clock)
            val goal = goals.create(draft).value()
            goals.update(goal.id, draft.copy(title = "Новое имя", deadline = now.plusSeconds(900)), GoalStatus.ACTIVE).value()
        }
        SqliteStore.open(path, clock).use { store ->
            val saved = GoalUseCases(store, clock).get(edited.id).value().goal
            assertEquals("Новое имя", saved.title)
            assertEquals(now.plusSeconds(900), saved.deadline)
            assertEquals(GoalStatus.ACTIVE, saved.status)
            assertEquals(edited, saved)
        }
    }

    @Test
    fun `invalid status or deadline leaves all goal fields and stages unchanged`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("test.sqlite3"), clock).use { store ->
            val goals = GoalUseCases(store, clock)
            val tasks = TaskUseCases(store, clock)
            val goal = goals.create(draft, GoalStatus.ACTIVE).value()
            tasks.create(goal.id, TaskDraft("Этап", "", now.plusSeconds(300))).value()
            val before = goals.get(goal.id).value()
            val badStatus = goals.update(goal.id, draft.copy(title = "Не сохранять"), GoalStatus.COMPLETED)
            assertEquals(ErrorCode.INVALID_STATUS, (badStatus as? Outcome.Failure)?.code)
            val badDeadline = goals.update(goal.id, draft.copy(deadline = now.plusSeconds(200)), GoalStatus.CANCELLED)
            assertEquals(ErrorCode.INVALID_DEADLINE, (badDeadline as? Outcome.Failure)?.code)
            assertEquals(before, goals.get(goal.id).value())
        }
    }

    @Test
    fun `reopening through goal form clears only last completion`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("test.sqlite3"), clock).use { store ->
            val goals = GoalUseCases(store, clock)
            val tasks = TaskUseCases(store, clock)
            val goal = goals.create(draft, GoalStatus.ACTIVE).value()
            val first = tasks.create(goal.id, TaskDraft("Первый этап", "", now.plusSeconds(100))).value()
            val second = tasks.create(goal.id, TaskDraft("Второй этап", "", now.plusSeconds(200))).value()
            tasks.setCompleted(first.id, true).value()
            tasks.setCompleted(second.id, true).value()
            assertEquals(GoalStatus.COMPLETED, goals.get(goal.id).value().goal.status)
            goals.update(goal.id, draft.copy(title = "Снова в работе"), GoalStatus.ACTIVE).value()
            val reopened = goals.get(goal.id).value()
            assertEquals("Снова в работе", reopened.goal.title)
            assertEquals(GoalStatus.ACTIVE, reopened.goal.status)
            assertNull(reopened.goal.completedAt)
            assertTrue(reopened.tasks.first().completed)
            assertFalse(reopened.tasks.last().completed)
            assertEquals(50, reopened.progress)
        }
    }

    private fun <T> Outcome<T>.value(): T = when (this) {
        is Outcome.Success -> value
        is Outcome.Failure -> error("$code: $message")
    }
}
