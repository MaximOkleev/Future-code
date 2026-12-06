package ru.futurecode.data

import java.time.Duration
import java.time.Instant
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Reminder

private object Reminders : Table("reminders") {
    val id = long("id").autoIncrement()
    val taskId = long("task_id")
    val deadlineSnapshot = long("deadline_snapshot")
    val remindAt = long("remind_at")
    val dismissedAt = long("dismissed_at").nullable()
    override val primaryKey = PrimaryKey(id)
}

class ReminderPersistence(private val store: SqliteStore) {
    suspend fun findDue(now: Instant, lead: Duration): List<Reminder> = store.writeTransaction {
        require(!lead.isNegative)
        val nowMillis = now.toEpochMilli()
        val latest = now.plus(lead)
        val due = mutableListOf<Reminder>()
        SqliteRepositories.goals.list().filter { it.status == GoalStatus.ACTIVE }.forEach { goal ->
            SqliteRepositories.tasks.list(goal.id)
                .filter { !it.completed && it.deadline >= now && it.deadline <= latest }
                .forEach { task ->
                    val snapshot = task.deadline.toEpochMilli()
                    val reminderAt = task.deadline.minus(lead).toEpochMilli()
                    val existing = Reminders.selectAll().where {
                        (Reminders.taskId eq task.id) and (Reminders.deadlineSnapshot eq snapshot)
                    }.toList()
                    if (existing.none { it[Reminders.dismissedAt] != null }) {
                        Reminders.insertIgnore {
                            it[taskId] = task.id
                            it[deadlineSnapshot] = snapshot
                            it[remindAt] = reminderAt
                            it[dismissedAt] = null
                        }
                        val row = Reminders.selectAll().where {
                            (Reminders.taskId eq task.id) and
                                (Reminders.deadlineSnapshot eq snapshot) and
                                (Reminders.remindAt eq reminderAt)
                        }.single()
                        if (row[Reminders.dismissedAt] == null && reminderAt <= nowMillis) {
                            due += Reminder(row[Reminders.id], task, goal.title, task.deadline, Instant.ofEpochMilli(reminderAt))
                        }
                    }
                }
        }
        due.sortedWith(compareBy({ it.task.deadline }, { it.task.id }))
    }

    suspend fun dismiss(id: Long, now: Instant): Boolean = store.writeTransaction {
        val row = Reminders.selectAll().where { Reminders.id eq id }.singleOrNull()
        if (row != null && row[Reminders.dismissedAt] == null) {
            Reminders.update({ Reminders.id eq id }) {
                it[dismissedAt] = now.toEpochMilli()
            }
        }
        row != null
    }
}
