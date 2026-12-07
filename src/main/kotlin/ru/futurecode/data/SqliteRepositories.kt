package ru.futurecode.data

import java.time.Instant
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import ru.futurecode.domain.model.Goal
import ru.futurecode.domain.model.GoalDraft
import ru.futurecode.domain.model.GoalStatus
import ru.futurecode.domain.model.Task
import ru.futurecode.domain.model.TaskDraft
import ru.futurecode.domain.repository.GoalRepository
import ru.futurecode.domain.repository.RepositoryTransaction
import ru.futurecode.domain.repository.TaskRepository

internal object SqliteRepositories : RepositoryTransaction {
    override val goals: GoalRepository = SqliteGoals
    override val tasks: TaskRepository = SqliteTasks
}

private object SqliteGoals : GoalRepository {
    override fun list(): List<Goal> =
        Goals.selectAll().orderBy(Goals.deadline to SortOrder.ASC, Goals.id to SortOrder.ASC).map(ResultRow::goal)

    override fun find(id: Long): Goal? =
        Goals.selectAll().where { Goals.id eq id }.singleOrNull()?.goal()

    override fun insert(draft: GoalDraft, createdAt: Instant, status: GoalStatus): Goal =
        Goals.insert {
            it[title] = draft.title
            it[description] = draft.description
            it[deadline] = draft.deadline.toEpochMilli()
            it[Goals.status] = status.name
            it[Goals.createdAt] = createdAt.toEpochMilli()
            it[completedAt] = null
        }.resultedValues!!.single().goal()

    override fun update(goal: Goal) {
        Goals.update({ Goals.id eq goal.id }) {
            it[title] = goal.title
            it[description] = goal.description
            it[deadline] = goal.deadline.toEpochMilli()
            it[status] = goal.status.name
            it[createdAt] = goal.createdAt.toEpochMilli()
            it[completedAt] = goal.completedAt?.toEpochMilli()
        }
    }

    override fun delete(id: Long) {
        Goals.deleteWhere { Goals.id eq id }
    }
}

private object SqliteTasks : TaskRepository {
    override fun list(goalId: Long): List<Task> =
        Tasks.selectAll().where { Tasks.goalId eq goalId }.orderBy(Tasks.position).map(ResultRow::task)

    override fun listForGoals(goalIds: List<Long>): List<Task> = goalIds.distinct().chunked(500).flatMap { ids ->
        Tasks.selectAll().where { Tasks.goalId inList ids }
            .orderBy(Tasks.goalId to SortOrder.ASC, Tasks.position to SortOrder.ASC).map(ResultRow::task)
    }

    override fun find(id: Long): Task? =
        Tasks.selectAll().where { Tasks.id eq id }.singleOrNull()?.task()

    override fun insert(goalId: Long, draft: TaskDraft, position: Int): Task =
        Tasks.insert {
            it[Tasks.goalId] = goalId
            it[title] = draft.title
            it[description] = draft.description
            it[deadline] = draft.deadline.toEpochMilli()
            it[Tasks.position] = position
            it[completed] = false
            it[completedAt] = null
        }.resultedValues!!.single().task()

    override fun update(task: Task) {
        Tasks.update({ Tasks.id eq task.id }) {
            it[goalId] = task.goalId
            it[title] = task.title
            it[description] = task.description
            it[deadline] = task.deadline.toEpochMilli()
            it[position] = task.position
            it[completed] = task.completed
            it[completedAt] = task.completedAt?.toEpochMilli()
        }
    }

    override fun delete(id: Long) {
        Tasks.deleteWhere { Tasks.id eq id }
    }
}

private fun ResultRow.goal() = Goal(
    id = this[Goals.id],
    title = this[Goals.title],
    description = this[Goals.description],
    deadline = Instant.ofEpochMilli(this[Goals.deadline]),
    status = GoalStatus.valueOf(this[Goals.status]),
    createdAt = Instant.ofEpochMilli(this[Goals.createdAt]),
    completedAt = this[Goals.completedAt]?.let(Instant::ofEpochMilli),
)

private fun ResultRow.task() = Task(
    id = this[Tasks.id],
    goalId = this[Tasks.goalId],
    title = this[Tasks.title],
    description = this[Tasks.description],
    deadline = Instant.ofEpochMilli(this[Tasks.deadline]),
    position = this[Tasks.position],
    completed = this[Tasks.completed],
    completedAt = this[Tasks.completedAt]?.let(Instant::ofEpochMilli),
)
