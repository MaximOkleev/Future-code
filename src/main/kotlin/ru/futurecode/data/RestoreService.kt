package ru.futurecode.data

import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.sql.DriverManager
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.sqlite.SQLiteConfig

internal class DatabaseSession private constructor(private val channel: FileChannel, private val lock: FileLock) : AutoCloseable {
    override fun close() {
        try { lock.release() } finally { channel.close() }
    }
    companion object {
        fun acquire(database: Path): DatabaseSession {
            val path = database.toAbsolutePath().normalize()
            Files.createDirectories(path.parent)
            val channel = FileChannel.open(path.resolveSibling("future-code.session.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE)
            try {
                val lock = channel.tryLock() ?: error("База уже открыта другим экземпляром приложения.")
                return DatabaseSession(channel, lock)
            } catch (failure: Throwable) {
                channel.close()
                throw failure
            }
        }
    }
}

internal class RestoreService(database: Path, private val clock: Clock) {
    private val live = database.toAbsolutePath().normalize()
    val pending: Path = live.resolveSibling("future-code.restore-pending.sqlite3")
    val recovery: Path = live.resolveSibling("future-code.before-restore.sqlite3")

    fun isPending(): Boolean = Files.isRegularFile(pending)

    suspend fun stage(source: Path): Unit = withContext(Dispatchers.IO) {
        val selected = source.toAbsolutePath().normalize()
        require(Files.isRegularFile(selected)) { "Выбранный файл не существует." }
        require(!sameFile(selected, live) && !sameFile(selected, pending)) { "Выберите отдельную резервную копию." }
        require(!isPending()) { "Сначала отмените уже запланированное восстановление." }
        verify(selected)
        Files.createDirectories(live.parent)
        val candidate = Files.createTempFile(live.parent, ".future-code-restore-", ".sqlite3")
        try {
            BackupService(selected).save(candidate)
            SqliteStore.open(candidate, clock).use { store ->
                store.read { goals.list().forEach { goal -> tasks.list(goal.id) } }
            }
            require(verify(candidate) == 4) { "Копия не мигрирована до актуальной схемы." }
            require(noSidecars(candidate)) { "Не удалось подготовить автономную копию." }
            Files.move(candidate, pending, StandardCopyOption.ATOMIC_MOVE)
        } finally { Files.deleteIfExists(candidate) }
    }

    suspend fun cancel(): Unit = withContext(Dispatchers.IO) { Files.deleteIfExists(pending); Unit }

    suspend fun applyPending(): Boolean = withContext(Dispatchers.IO) {
        if (!isPending()) return@withContext false
        require(verify(pending) == 4) { "Отложенная копия имеет устаревшую схему." }
        require(noSidecars(pending) && noSidecars(live)) { "Закройте все экземпляры приложения и завершите восстановление после корректного закрытия базы." }
        if (Files.exists(live)) BackupService(live).save(recovery)
        require(noSidecars(live)) { "База используется другим процессом." }
        Files.move(pending, live, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        true
    }

    private fun noSidecars(path: Path): Boolean = listOf("-wal", "-shm", "-journal").none { Files.exists(Path.of("$path$it")) }

    private fun sameFile(first: Path, second: Path): Boolean = first == second ||
        (Files.exists(first) && Files.exists(second) && Files.isSameFile(first, second))

    private fun verify(path: Path): Int {
        Class.forName("org.sqlite.JDBC")
        val config = SQLiteConfig().apply { setReadOnly(true); setBusyTimeout(5000) }
        return DriverManager.getConnection("jdbc:sqlite:$path", config.toProperties()).use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery("PRAGMA integrity_check").use { rows ->
                    require(rows.next() && rows.getString(1) == "ok" && !rows.next()) { "Файл базы повреждён." }
                }
                statement.executeQuery("PRAGMA foreign_key_check").use { rows -> require(!rows.next()) { "В базе нарушены связи." } }
                val version = statement.executeQuery("SELECT value FROM settings WHERE key='schema_version'").use { rows ->
                    require(rows.next()) { "В базе нет версии схемы." }
                    val number = rows.getString(1).toIntOrNull()
                    require(number != null && number in 1..4 && !rows.next()) { "Неподдерживаемая версия базы FutureCode." }
                    number
                }
                val required = mapOf(
                    "goals" to setOf("id", "title", "description", "deadline", "status", "created_at", "completed_at"),
                    "tasks" to (setOf("id", "goal_id", "title", "description", "deadline", "position", "completed", "completed_at") + if (version >= 3) setOf("reminder_generation") else emptySet()),
                    "reminders" to (setOf("id", "task_id", "deadline_snapshot", "remind_at", "dismissed_at") + (if (version >= 2) setOf("snoozed_until") else emptySet()) + (if (version >= 3) setOf("generation") else emptySet())),
                    "settings" to setOf("key", "value"),
                )
                required.forEach { (table, columns) ->
                    statement.executeQuery("PRAGMA table_info($table)").use { rows ->
                        val actual = mutableSetOf<String>()
                        while (rows.next()) actual += rows.getString("name")
                        require(actual.containsAll(columns)) { "Файл не является базой FutureCode." }
                    }
                }
                for ((table, parent, column) in listOf(Triple("tasks", "goals", "goal_id"), Triple("reminders", "tasks", "task_id"))) {
                    statement.executeQuery("PRAGMA foreign_key_list($table)").use { rows ->
                        var valid = false
                        while (rows.next()) if (rows.getString("table") == parent && rows.getString("from") == column && rows.getString("to") == "id" && rows.getString("on_delete").equals("CASCADE", true)) valid = true
                        require(valid) { "В резервной копии отсутствуют обязательные связи." }
                    }
                }
                if (version >= 3) statement.executeQuery("SELECT 1 FROM sqlite_master WHERE type='trigger' AND name='task_deadline_reminder_generation'").use { rows ->
                    require(rows.next()) { "Отсутствует триггер поколений напоминаний." }
                }
                validateRestoreContent(statement, version)
                version
            }
        }
    }
}
