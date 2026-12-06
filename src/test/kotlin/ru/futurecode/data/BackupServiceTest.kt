package ru.futurecode.data

import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class BackupServiceTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `native backup includes committed WAL data and excludes an uncommitted transaction`() = runBlocking {
        Class.forName("org.sqlite.JDBC")
        val source = directory.resolve("live.sqlite3")
        val destination = directory.resolve("saved.sqlite3")
        DriverManager.getConnection("jdbc:sqlite:$source").use { writer ->
            writer.createStatement().use { statement ->
                statement.execute("PRAGMA journal_mode=WAL")
                statement.execute("CREATE TABLE sample (value TEXT NOT NULL)")
                statement.execute("INSERT INTO sample VALUES ('сохранено')")
            }
            writer.autoCommit = false
            writer.createStatement().use { it.execute("INSERT INTO sample VALUES ('ещё не сохранено')") }
            BackupService(source).save(destination)
            writer.commit()
        }
        DriverManager.getConnection("jdbc:sqlite:$destination").use { copy ->
            copy.createStatement().use { statement ->
                statement.executeQuery("SELECT value FROM sample").use { rows ->
                    assertTrue(rows.next())
                    assertEquals("сохранено", rows.getString(1))
                    assertTrue(!rows.next())
                }
            }
        }
        Files.list(directory).use { files ->
            assertTrue(files.noneMatch { it.fileName.toString().startsWith(".future-code-backup-") })
        }
    }

    @Test
    fun `source cannot be selected as backup destination`() {
        val source = directory.resolve("live.sqlite3")
        Files.write(source, byteArrayOf(1, 2, 3))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { BackupService(source).save(source) }
        }
        assertArrayEquals(byteArrayOf(1, 2, 3), Files.readAllBytes(source))
    }

    @Test
    fun `failed backup preserves the existing destination`() {
        val source = directory.resolve("damaged.sqlite3")
        val destination = directory.resolve("previous.sqlite3")
        Files.writeString(source, "invalid SQLite file")
        val previous = byteArrayOf(10, 20, 30)
        Files.write(destination, previous)
        assertThrows(Exception::class.java) {
            runBlocking { BackupService(source).save(destination) }
        }
        assertArrayEquals(previous, Files.readAllBytes(destination))
        Files.list(directory).use { files ->
            assertTrue(files.noneMatch { it.fileName.toString().startsWith(".future-code-backup-") })
        }
    }
}
