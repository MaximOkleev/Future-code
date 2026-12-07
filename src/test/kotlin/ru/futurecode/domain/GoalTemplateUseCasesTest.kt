package ru.futurecode.domain

import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import ru.futurecode.data.SqliteStore
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.service.*

class GoalTemplateUseCasesTest {
    private val now = Instant.parse("2026-12-07T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `all templates create independent ordered stages and leave goal created`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("templates.sqlite3"), clock).use { store ->
            val service = GoalTemplateUseCases(store, clock)
            val deadline = now.plusSeconds(14 * 86400L)
            for (template in goalTemplates) {
                val result = service.create(template, template.title, deadline) as Outcome.Success
                val details = result.value
                assertEquals(GoalStatus.CREATED, details.goal.status)
                assertEquals(0, details.progress)
                assertEquals(template.stages, details.tasks.map { it.title })
                val preview = (previewTemplate(template, deadline, clock) as Outcome.Success).value
                assertEquals(preview.map { it.deadline }, details.tasks.map { it.deadline })
                assertTrue(details.tasks.all { !it.completed && it.goalId == details.goal.id })
                assertTrue(details.tasks.zipWithNext().all { (a,b) -> a.deadline < b.deadline })
                assertEquals(deadline, details.tasks.last().deadline)
                assertEquals(details, (GoalUseCases(store, clock).get(details.goal.id) as Outcome.Success).value)
            }
        }
    }

    @Test
    fun `preview rejects short deadlines and unknown templates`() {
        assertEquals(ErrorCode.INVALID_DEADLINE, (previewTemplate(goalTemplates.first(), now.plusSeconds(60), clock) as Outcome.Failure).code)
        assertEquals(ErrorCode.CONFLICT, (previewTemplate(GoalTemplate("Неизвестный", "", listOf("Этап")), now.plusSeconds(14 * 86400L), clock) as Outcome.Failure).code)
    }

    @Test
    fun `invalid template deadlines and blank names make no partial writes`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("invalid.sqlite3"), clock).use { store ->
            val service = GoalTemplateUseCases(store, clock)
            val before = store.read { goals.list() }
            assertEquals(ErrorCode.INVALID_DEADLINE, (service.create(goalTemplates.first(), "Цель", now.plusSeconds(60)) as Outcome.Failure).code)
            assertEquals(ErrorCode.INVALID_TITLE, (service.create(goalTemplates.first(), "  ", now.plusSeconds(14 * 86400L)) as Outcome.Failure).code)
            assertEquals(before, store.read { goals.list() })
        }
    }
}
