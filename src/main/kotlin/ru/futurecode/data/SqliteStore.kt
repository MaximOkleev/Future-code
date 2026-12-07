package ru.futurecode.data

import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.time.Clock
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.DatabaseConfig
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.jetbrains.exposed.sql.transactions.transaction
import ru.futurecode.domain.repository.RepositoryTransaction
import ru.futurecode.domain.repository.UnitOfWork

class SqliteStore private constructor(
    private val reader: Database,
    private val writer: Database,
) : UnitOfWork, AutoCloseable {
    private val writeLock = Mutex()
    private val signals = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override val changes = signals.asSharedFlow()

    override suspend fun <T> read(block: RepositoryTransaction.() -> T): T =
        readTransaction { SqliteRepositories.block() }

    override suspend fun <T> write(block: RepositoryTransaction.() -> T): T =
        writeTransaction { SqliteRepositories.block() }

    suspend fun setting(key: String): String? =
        readTransaction { readSetting(key) }

    suspend fun setSetting(key: String, value: String) {
        require(key != SCHEMA_VERSION && key != DEMO_SEEDED)
        writeTransaction { writeSetting(key, value) }
    }

    internal suspend fun <T> readTransaction(block: Transaction.() -> T): T =
        withContext(Dispatchers.IO) { transaction(reader, block) }

    internal suspend fun <T> writeTransaction(notify: Boolean = true, block: Transaction.() -> T): T =
        withContext(Dispatchers.IO) {
            writeLock.withLock {
                val result = transaction(writer, block)
                if (notify) signals.tryEmit(Unit)
                result
            }
        }

    override fun close() {
        TransactionManager.closeAndUnregister(reader)
        TransactionManager.closeAndUnregister(writer)
    }

    companion object {
        suspend fun open(path: Path, clock: Clock): SqliteStore = withContext(Dispatchers.IO) {
            val location = path.toAbsolutePath().normalize()
            Files.createDirectories(location.parent)
            Class.forName("org.sqlite.JDBC")
            val store = SqliteStore(connect(location, readOnly = true), connect(location, readOnly = false))
            try {
                transaction(store.writer) {
                    migrate()
                    seedDemo(clock)
                }
                store
            } catch (failure: Throwable) {
                store.close()
                throw failure
            }
        }

        private fun connect(location: Path, readOnly: Boolean): Database = Database.connect(
            getNewConnection = {
                val properties = Properties().apply {
                    setProperty("foreign_keys", "true")
                    setProperty("busy_timeout", "5000")
                    setProperty("transaction_mode", if (readOnly) "DEFERRED" else "IMMEDIATE")
                }
                val connection = DriverManager.getConnection("jdbc:sqlite:$location", properties)
                try {
                    if (readOnly) connection.createStatement().use { it.execute("PRAGMA query_only = ON") }
                    connection
                } catch (failure: Throwable) {
                    connection.close()
                    throw failure
                }
            },
            databaseConfig = DatabaseConfig { defaultMaxAttempts = 1 },
        )
    }
}

fun defaultDatabasePath(): Path {
    val directory = System.getenv("LOCALAPPDATA")?.takeIf(String::isNotBlank)?.let(Path::of)
        ?: Path.of(System.getProperty("user.home"), ".local", "share")
    return directory.resolve("FutureCode").resolve("future-code.sqlite3")
}
