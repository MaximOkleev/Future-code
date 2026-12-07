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
    val reminderGeneration = long("reminder_generation").default(0)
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
                    reminder_generation INTEGER NOT NULL DEFAULT 0,
                    UNIQUE (goal_id, position)
                )
            """.trimIndent())
            createReminderTable("reminders")
            installReminderGenerationTrigger()
            writeSetting(SCHEMA_VERSION, "4")
        }
        "1" -> {
            exec("ALTER TABLE reminders ADD COLUMN snoozed_until INTEGER")
            upgradeReminderGeneration()
            rebuildReminderTable()
        }
        "2" -> {
            upgradeReminderGeneration()
            rebuildReminderTable()
        }
        "3" -> rebuildReminderTable()
        "4" -> Unit
        else -> error("Неподдерживаемая версия базы данных: $version")
    }
}

private fun Transaction.upgradeReminderGeneration() {
    exec("ALTER TABLE tasks ADD COLUMN reminder_generation INTEGER NOT NULL DEFAULT 0")
    exec("ALTER TABLE reminders ADD COLUMN generation INTEGER NOT NULL DEFAULT 0")
    installReminderGenerationTrigger()
}

private fun Transaction.installReminderGenerationTrigger() {
    exec("""CREATE TRIGGER IF NOT EXISTS task_deadline_reminder_generation
        AFTER UPDATE OF deadline ON tasks WHEN NEW.deadline != OLD.deadline
        BEGIN UPDATE tasks SET reminder_generation = OLD.reminder_generation + 1 WHERE id = NEW.id; END""")
}

private fun Transaction.createReminderTable(name: String) {
    require(name == "reminders" || name == "reminders_v4")
    exec("""CREATE TABLE $name (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        task_id INTEGER NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
        deadline_snapshot INTEGER NOT NULL,
        remind_at INTEGER NOT NULL,
        dismissed_at INTEGER,
        snoozed_until INTEGER,
        generation INTEGER NOT NULL DEFAULT 0,
        UNIQUE (task_id, deadline_snapshot, generation)
    )""")
}

private fun Transaction.rebuildReminderTable() {
    createReminderTable("reminders_v4")
    exec("""INSERT INTO reminders_v4(id, task_id, deadline_snapshot, remind_at, dismissed_at, snoozed_until, generation)
        SELECT id, task_id, deadline_snapshot, remind_at - generation, dismissed_at, snoozed_until, generation
        FROM (SELECT *, ROW_NUMBER() OVER (
            PARTITION BY task_id, deadline_snapshot, generation
            ORDER BY dismissed_at IS NULL, snoozed_until IS NULL, id
        ) AS rn FROM reminders) WHERE rn = 1""")
    exec("""INSERT INTO sqlite_sequence(name, seq)
        SELECT 'reminders_v4', seq FROM sqlite_sequence WHERE name = 'reminders'
        AND NOT EXISTS (SELECT 1 FROM sqlite_sequence WHERE name = 'reminders_v4')""")
    exec("""UPDATE sqlite_sequence SET seq = MAX(seq, COALESCE(
        (SELECT seq FROM sqlite_sequence WHERE name = 'reminders'), 0))
        WHERE name = 'reminders_v4'""")
    exec("DROP TABLE reminders")
    exec("ALTER TABLE reminders_v4 RENAME TO reminders")
    writeSetting(SCHEMA_VERSION, "4")
}
