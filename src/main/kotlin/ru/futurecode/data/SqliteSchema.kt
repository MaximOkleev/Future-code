package ru.futurecode.data

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.Transaction
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.upsert

internal object Goals : Table("goals") {
    val id = long("id").autoIncrement()
    val title = text("title")
    val description = text("description")
    val deadline = long("deadline")
    val status = text("status")
    val createdAt = long("created_at")
    val completedAt = long("completed_at").nullable()
    override val primaryKey = PrimaryKey(id)
}

internal object Tasks : Table("tasks") {
    val id = long("id").autoIncrement()
    val goalId = long("goal_id")
    val title = text("title")
    val description = text("description")
    val deadline = long("deadline")
    val position = integer("position")
    val completed = bool("completed")
    val completedAt = long("completed_at").nullable()
    override val primaryKey = PrimaryKey(id)
}

private object Settings : Table("settings") {
    val key = text("key")
    val value = text("value")
    override val primaryKey = PrimaryKey(key)
}

internal const val SCHEMA_VERSION = "schema_version"
internal const val DEMO_SEEDED = "demo_seeded"

internal fun readSetting(key: String): String? =
    Settings.selectAll().where { Settings.key eq key }.singleOrNull()?.get(Settings.value)

internal fun writeSetting(key: String, value: String) {
    Settings.upsert {
        it[Settings.key] = key
        it[Settings.value] = value
    }
}

internal fun Transaction.migrate() {
    exec("CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)")
    when (val version = readSetting(SCHEMA_VERSION)) {
        null -> {
            exec("""
                CREATE TABLE goals (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL,
                    deadline INTEGER NOT NULL,
                    status TEXT NOT NULL CHECK (status IN ('CREATED', 'ACTIVE', 'COMPLETED', 'CANCELLED')),
                    created_at INTEGER NOT NULL,
                    completed_at INTEGER
                )
            """.trimIndent())
            exec("""
                CREATE TABLE tasks (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    goal_id INTEGER NOT NULL REFERENCES goals(id) ON DELETE CASCADE,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL,
                    deadline INTEGER NOT NULL,
                    position INTEGER NOT NULL CHECK (position >= 0),
                    completed INTEGER NOT NULL CHECK (completed IN (0, 1)),
                    completed_at INTEGER,
                    UNIQUE (goal_id, position)
                )
            """.trimIndent())
            exec("""
                CREATE TABLE reminders (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
                    deadline_snapshot INTEGER NOT NULL,
                    remind_at INTEGER NOT NULL,
                    dismissed_at INTEGER,
                    snoozed_until INTEGER,
                    UNIQUE (task_id, deadline_snapshot, remind_at)
                )
            """.trimIndent())
            writeSetting(SCHEMA_VERSION, "2")
        }
        "1" -> {
            exec("ALTER TABLE reminders ADD COLUMN snoozed_until INTEGER")
            writeSetting(SCHEMA_VERSION, "2")
        }
        "2" -> Unit
        else -> error("Неподдерживаемая версия базы данных: $version")
    }
}
