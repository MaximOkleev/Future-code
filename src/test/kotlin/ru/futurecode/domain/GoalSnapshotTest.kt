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
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.service.GoalUseCases
import ru.futurecode.domain.service.Outcome

class GoalSnapshotTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `snapshot contains every goal including empty goals and matches individual details`(@TempDir dir: Path) = runBlocking {
        SqliteStore.open(dir.resolve("snapshot.sqlite3"), clock).use { store ->
            val service = GoalUseCases(store, clock)
            val empty = (service.create(GoalDraft("Без этапов", "", clock.instant().plusSeconds(3600))) as Outcome.Success).value
            val snapshot = (service.listDetails() as Outcome.Success).value
            assertEquals(6, snapshot.size)
            assertEquals(empty.id, snapshot.single { it.goal.id == empty.id }.goal.id)
            assertTrue(snapshot.single { it.goal.id == empty.id }.tasks.isEmpty())
            assertTrue(snapshot.zipWithNext().all { (a, b) -> a.goal.deadline <= b.goal.deadline })
            for (group in snapshot) {
                assertEquals((service.get(group.goal.id) as Outcome.Success).value, group)
            }
            store.write { goals.list().forEach { goals.delete(it.id) } }
            assertTrue((service.listDetails() as Outcome.Success).value.isEmpty())
        }
    }
}
