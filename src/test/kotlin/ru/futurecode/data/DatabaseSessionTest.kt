package ru.futurecode.data

import java.nio.file.Path
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DatabaseSessionTest {
    @Test
    fun `session releases lock after an exception`(@TempDir dir: Path) {
        val database = dir.resolve("future-code.sqlite3")
        val failure = IllegalStateException("test failure")
        val result = runCatching { DatabaseSession.acquire(database).use { throw failure } }
        assertSame(failure, result.exceptionOrNull())
        DatabaseSession.acquire(database).use { }
    }

    @Test
    fun `session releases lock when coroutine is cancelled`(@TempDir dir: Path) = runBlocking {
        val database = dir.resolve("future-code.sqlite3")
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            DatabaseSession.acquire(database).use { awaitCancellation() }
        }
        assertTrue(runCatching { DatabaseSession.acquire(database).use { } }.isFailure)
        job.cancelAndJoin()
        DatabaseSession.acquire(database).use { }
    }
}
