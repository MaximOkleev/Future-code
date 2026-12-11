package ru.futurecode.domain.model

import java.time.Instant

enum class GoalStatus {
    CREATED, ACTIVE, COMPLETED, CANCELLED;

    val acceptsReminders: Boolean get() = this == CREATED || this == ACTIVE
}

data class Goal(
    val id: Long,
    val title: String,
    val description: String,
    val deadline: Instant,
    val status: GoalStatus,
    val createdAt: Instant,
    val completedAt: Instant? = null,
)

data class Task(
    val id: Long,
    val goalId: Long,
    val title: String,
    val description: String,
    val deadline: Instant,
    val position: Int,
    val completed: Boolean = false,
    val completedAt: Instant? = null,
)

data class GoalDraft(val title: String, val description: String, val deadline: Instant)

data class TaskDraft(val title: String, val description: String, val deadline: Instant)

data class GoalDetails(val goal: Goal, val tasks: List<Task>, val progress: Int)

data class ReportGroup(
    val goal: Goal,
    val tasks: List<Task>,
    val progress: Int,
    val currentTaskId: Long?,
)

data class Reminder(
    val id: Long,
    val task: Task,
    val goalTitle: String,
    val deadlineSnapshot: Instant,
    val remindAt: Instant,
)
