package ru.futurecode.data

import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.service.GoalUseCases
import ru.futurecode.domain.service.Outcome

class RestoreServiceTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `restore only changes live data on next open and keeps previous copy`(@TempDir dir: Path) = runBlocking {
        val live = dir.resolve("future-code.sqlite3")
        val backup = dir.resolve("backup.sqlite3")
        val restore = RestoreService(live, clock)
        SqliteStore.open(live, clock).use { store ->
            BackupService(live).save(backup)
            val goal = GoalUseCases(store, clock).create(GoalDraft("После копирования", "", clock.instant().plusSeconds(86400))) as Outcome.Success
            restore.stage(backup)
            assertTrue(restore.isPending())
            assertNotNull(store.read { goals.find(goal.value.id) })
        }
        DatabaseSession.acquire(live).use { assertTrue(restore.applyPending()) }
        assertFalse(restore.isPending())
        SqliteStore.open(live, clock).use { assertTrue(it.read { goals.list().none { goal -> goal.title == "После копирования" } }) }
        SqliteStore.open(restore.recovery, clock).use { assertTrue(it.read { goals.list().any { goal -> goal.title == "После копирования" } }) }
    }

    @Test
    fun `invalid backup and cancellation preserve active database`(@TempDir dir: Path) = runBlocking {
        val live = dir.resolve("future-code.sqlite3")
        val backup = dir.resolve("backup.sqlite3")
        val invalid = dir.resolve("invalid.sqlite3")
        Files.writeString(invalid, "not SQLite")
        val restore = RestoreService(live, clock)
        SqliteStore.open(live, clock).use { store ->
            val before = store.read { goals.list() }
            assertTrue(runCatching { restore.stage(invalid) }.isFailure)
            assertTrue(runCatching { restore.stage(live) }.isFailure)
            assertFalse(restore.isPending())
            BackupService(live).save(backup)
            restore.stage(backup)
            restore.cancel()
            assertFalse(restore.isPending())
            assertEquals(before, store.read { goals.list() })
        }
        assertFalse(restore.applyPending())
    }

    @Test
    fun `structurally valid backup with invalid stage order cannot replace live data`(@TempDir dir: Path) = runBlocking {
        val live = dir.resolve("future-code.sqlite3")
        val backup = dir.resolve("backup.sqlite3")
        val restore = RestoreService(live, clock)
        SqliteStore.open(live, clock).use { store ->
            val before = store.read { goals.list() }
            BackupService(live).save(backup)
            DriverManager.getConnection("jdbc:sqlite:$backup").use { connection ->
                connection.createStatement().use { statement ->
                    statement.executeUpdate("UPDATE tasks SET deadline=(SELECT MIN(t.deadline) FROM tasks t WHERE t.goal_id=tasks.goal_id) WHERE position=2")
                }
            }
            assertTrue(runCatching { restore.stage(backup) }.isFailure)
            assertFalse(restore.isPending())
            assertEquals(before, store.read { goals.list() })
        }
        assertFalse(restore.applyPending())
    }

    @Test
    fun `modified pending backup is rechecked before startup replacement`(@TempDir dir: Path) = runBlocking {
        val live = dir.resolve("future-code.sqlite3")
        val backup = dir.resolve("backup.sqlite3")
        val restore = RestoreService(live, clock)
        val before = SqliteStore.open(live, clock).use { store ->
            BackupService(live).save(backup)
            restore.stage(backup)
            store.read { goals.list() }
        }
        DriverManager.getConnection("jdbc:sqlite:${restore.pending}").use { connection ->
            connection.createStatement().use { statement ->
                statement.executeUpdate("UPDATE tasks SET deadline=deadline+315360000000 WHERE position=1")
            }
        }
        DatabaseSession.acquire(live).use {
            assertTrue(runCatching { restore.applyPending() }.isFailure)
        }
        assertTrue(restore.isPending())
        assertFalse(Files.exists(restore.recovery))
        SqliteStore.open(live, clock).use { assertEquals(before, it.read { goals.list() }) }
        restore.cancel()
    }

    @Test
    fun `only one session can own a database`(@TempDir dir: Path) {
        val live = dir.resolve("future-code.sqlite3")
        DatabaseSession.acquire(live).use {
            assertTrue(runCatching { DatabaseSession.acquire(live) }.isFailure)
        }
        DatabaseSession.acquire(live).use { }
    }
}
