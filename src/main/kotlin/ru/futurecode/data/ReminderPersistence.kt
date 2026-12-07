package ru.futurecode.data

import java.time.Duration
import java.time.Instant
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Reminder
import ru.futurecode.domain.model.Task
import ru.futurecode.notifications.ReminderEntry
import ru.futurecode.notifications.ReminderState
import ru.futurecode.notifications.reminderState

private object Reminders : Table("reminders") {
    val id = long("id").autoIncrement()
    val taskId = long("task_id")
    val deadlineSnapshot = long("deadline_snapshot")
    val remindAt = long("remind_at")
    val dismissedAt = long("dismissed_at").nullable()
    val snoozedUntil = long("snoozed_until").nullable()
    val generation = long("generation").default(0)
    override val primaryKey = PrimaryKey(id)
}

class ReminderPersistence(private val store: SqliteStore) {
    suspend fun findDue(now: Instant, lead: Duration): List<Reminder> =
        synchronize(now, lead).filter { it.state == ReminderState.PENDING }.map { it.reminder }

    suspend fun synchronize(now: Instant, lead: Duration): List<ReminderEntry> = store.writeTransaction(notify = false) {
        require(!lead.isNegative)
        val latest = now.plus(lead)
        val goals = SqliteRepositories.goals.list().associateBy { it.id }
        val taskRows = Tasks.selectAll().toList()
        val generations = taskRows.associate { it[Tasks.id] to it[Tasks.reminderGeneration] }
        val taskMap = taskRows.mapNotNull { row ->
            val goal = goals[row[Tasks.goalId]] ?: return@mapNotNull null
            val task = Task(
                id = row[Tasks.id], goalId = row[Tasks.goalId], title = row[Tasks.title],
                description = row[Tasks.description], deadline = Instant.ofEpochMilli(row[Tasks.deadline]),
                position = row[Tasks.position], completed = row[Tasks.completed],
                completedAt = row[Tasks.completedAt]?.let(Instant::ofEpochMilli),
            )
            task.id to (goal to task)
        }.toMap()
        val existing = Reminders.selectAll().map { Triple(it[Reminders.taskId], it[Reminders.deadlineSnapshot], it[Reminders.generation]) }.toSet()
        taskMap.values.forEach { (goal, task) ->
            val generation = generations.getValue(task.id)
            val key = Triple(task.id, task.deadline.toEpochMilli(), generation)
            if (goal.status == GoalStatus.ACTIVE && !task.completed && task.deadline <= latest && key !in existing) {
                Reminders.insertIgnore {
                    it[taskId] = task.id
                    it[deadlineSnapshot] = task.deadline.toEpochMilli()
                    it[remindAt] = task.deadline.minus(lead).toEpochMilli()
                    it[dismissedAt] = null
                    it[snoozedUntil] = null
                    it[Reminders.generation] = generation
                }
            }
        }
        Reminders.selectAll().mapNotNull { row ->
                val (goal, task) = taskMap[row[Reminders.taskId]] ?: return@mapNotNull null
                val snapshot = Instant.ofEpochMilli(row[Reminders.deadlineSnapshot])
                val dismissed = row[Reminders.dismissedAt]?.let(Instant::ofEpochMilli)
                val snoozed = row[Reminders.snoozedUntil]?.let(Instant::ofEpochMilli)
                val state = if (row[Reminders.generation] != generations[task.id]) ReminderState.RESCHEDULED
                    else reminderState(now, task.deadline, snapshot, task.completed, goal.status == GoalStatus.ACTIVE, dismissed, snoozed, latest)
                ReminderEntry(
                    Reminder(row[Reminders.id], task, goal.title, snapshot, Instant.ofEpochMilli(row[Reminders.remindAt])),
                    state, snoozed, dismissed,
                )
            }.sortedWith(compareBy<ReminderEntry>({ it.state != ReminderState.PENDING }, { it.reminder.deadlineSnapshot }, { it.reminder.id }))
    }

    suspend fun dismiss(id: Long, now: Instant): Boolean = store.writeTransaction(notify = false) {
        val row = Reminders.selectAll().where { Reminders.id eq id }.singleOrNull() ?: return@writeTransaction false
        if (row[Reminders.dismissedAt] == null) {
            Reminders.update({ Reminders.id eq id }) {
                it[dismissedAt] = now.toEpochMilli()
                it[snoozedUntil] = null
            }
        }
        true
    }

    suspend fun snooze(id: Long, now: Instant, until: Instant): Boolean = store.writeTransaction(notify = false) {
        require(until > now)
        val row = Reminders.selectAll().where { Reminders.id eq id }.singleOrNull() ?: return@writeTransaction false
        if (row[Reminders.dismissedAt] != null) return@writeTransaction false
        val task = SqliteRepositories.tasks.find(row[Reminders.taskId]) ?: return@writeTransaction false
        val goal = SqliteRepositories.goals.find(task.goalId) ?: return@writeTransaction false
        val generation = Tasks.selectAll().where { Tasks.id eq task.id }.single()[Tasks.reminderGeneration]
        if (task.completed || goal.status != GoalStatus.ACTIVE || task.deadline.toEpochMilli() != row[Reminders.deadlineSnapshot] || generation != row[Reminders.generation]) return@writeTransaction false
        Reminders.update({ Reminders.id eq id }) { it[snoozedUntil] = until.toEpochMilli() }
        true
    }
}
