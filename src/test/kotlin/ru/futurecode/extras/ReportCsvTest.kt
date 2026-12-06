package ru.futurecode.extras

import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.ReportGroup
import ru.futurecode.domain.model.Task

class ReportCsvTest {
    @TempDir
    lateinit var directory: Path

    private val now = Instant.parse("2026-12-05T12:00:00Z")

    @Test
    fun `CSV exports active goals with Russian dates and safely escaped user content`() = runBlocking {
        val goal = Goal(1, "=1+1", "Строка; \"цитата\"\nПродолжение", now, GoalStatus.ACTIVE, now)
        val task = Task(1, 1, " \t+SUM(A1)", "@текст", now, 1)
        val hidden = goal.copy(id = 2, title = "Завершённая цель", status = GoalStatus.COMPLETED)
        val destination = directory.resolve("report.csv")
        exportReportCsv(
            listOf(ReportGroup(goal, listOf(task), 0, task.id), ReportGroup(hidden, emptyList(), 100, null)),
            ZoneId.of("Europe/Moscow"),
            destination,
        )
        val text = Files.readString(destination)
        assertTrue(text.startsWith("\uFEFF\"Цель\";"))
        assertTrue(text.contains("\"'=1+1\""))
        assertTrue(text.contains("\"Строка; \"\"цитата\"\"\nПродолжение\""))
        assertTrue(text.contains("\"' \t+SUM(A1)\""))
        assertTrue(text.contains("\"'@текст\""))
        assertTrue(text.contains("\"05.12.2026 15:00\""))
        assertTrue(text.contains("\"Текущий этап\""))
        assertTrue(!text.contains("Завершённая цель"))
        assertTrue(text.endsWith("\r\n"))
    }

    @Test
    fun `CSV keeps an active goal with no tasks and replaces selected output atomically`() = runBlocking {
        val goal = Goal(1, "План", "", now, GoalStatus.ACTIVE, now)
        val destination = directory.resolve("report.csv")
        Files.writeString(destination, "previous report")
        exportReportCsv(listOf(ReportGroup(goal, emptyList(), 0, null)), ZoneId.of("UTC"), destination)
        assertEquals(2, Files.readString(destination).lineSequence().filter(String::isNotEmpty).count())
        Files.list(directory).use { files ->
            assertEquals(listOf("report.csv"), files.map { it.fileName.toString() }.toList())
        }
    }
}
