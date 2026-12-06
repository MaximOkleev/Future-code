package ru.futurecode.data

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.sql.DriverManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.sqlite.SQLiteConfig
import org.sqlite.SQLiteConnection
import org.sqlite.SQLiteErrorCode

class BackupService(private val databasePath: Path) {
    /** Existing destinations may be replaced after the caller has confirmed replacement. */
    suspend fun save(destination: Path): Unit = withContext(Dispatchers.IO) {
        val source = databasePath.toAbsolutePath().normalize()
        val target = destination.toAbsolutePath().normalize()
        require(Files.isRegularFile(source)) { "Исходная база данных не найдена." }
        requireDifferentFile(source, target)
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, ".future-code-backup-", ".sqlite3")
        try {
            Class.forName("org.sqlite.JDBC")
            val config = SQLiteConfig().apply {
                setReadOnly(true)
                setBusyTimeout(5000)
            }
            DriverManager.getConnection("jdbc:sqlite:$source", config.toProperties()).use { connection ->
                val sqlite = connection.unwrap(SQLiteConnection::class.java)
                val result = sqlite.database.backup("main", temporary.toString(), null)
                check(result == SQLiteErrorCode.SQLITE_OK.code) { "Не удалось создать резервную копию базы данных." }
            }
            verifyBackup(temporary)
            currentCoroutineContext().ensureActive()
            requireDifferentFile(source, target)
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
            Files.deleteIfExists(Path.of("$temporary-wal"))
            Files.deleteIfExists(Path.of("$temporary-shm"))
            Files.deleteIfExists(Path.of("$temporary-journal"))
        }
    }

    private fun requireDifferentFile(source: Path, target: Path) {
        val protectedFiles = listOf(source, Path.of("$source-wal"), Path.of("$source-shm"), Path.of("$source-journal"))
        require(protectedFiles.none { file ->
            file == target || (Files.exists(file) && Files.exists(target) && Files.isSameFile(file, target))
        }) {
            "Выберите файл, отличный от рабочей базы данных."
        }
    }

    private fun verifyBackup(path: Path) {
        val config = SQLiteConfig().apply { setBusyTimeout(5000) }
        DriverManager.getConnection("jdbc:sqlite:$path", config.toProperties()).use { connection ->
            connection.createStatement().use { statement ->
                // Online backup preserves the source journal mode. Normalize the standalone
                // copy before moving it so opening a WAL source leaves no temporary sidecars.
                statement.executeQuery("PRAGMA journal_mode=DELETE").use { result ->
                    check(result.next() && result.getString(1).equals("delete", ignoreCase = true)) {
                        "Не удалось подготовить резервную копию для переноса."
                    }
                }
                statement.executeQuery("PRAGMA integrity_check").use { result ->
                    check(result.next() && result.getString(1) == "ok" && !result.next()) {
                        "Проверка резервной копии выявила повреждение."
                    }
                }
                statement.executeQuery("PRAGMA foreign_key_check").use { result ->
                    check(!result.next()) { "В резервной копии нарушены связи данных." }
                }
            }
        }
    }
}
