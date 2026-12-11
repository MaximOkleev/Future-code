package ru.futurecode.notifications

import java.time.Instant
import ru.futurecode.domain.model.Reminder

enum class ReminderState(val label: String) {
    PENDING("Ожидает"), SNOOZED("Отложено"), DISMISSED("Закрыто"),
    COMPLETED("Этап выполнен"), INACTIVE("Цель завершена или отменена"), RESCHEDULED("Срок изменён"),
    UPCOMING("Ожидает срока"),
}

data class ReminderEntry(
    val reminder: Reminder,
    val state: ReminderState,
    val snoozedUntil: Instant?,
    val dismissedAt: Instant?,
)

internal fun reminderState(
    now: Instant,
    currentDeadline: Instant,
    deadlineSnapshot: Instant,
    completed: Boolean,
    active: Boolean,
    dismissedAt: Instant?,
    snoozedUntil: Instant?,
    threshold: Instant,
): ReminderState = when {
    currentDeadline != deadlineSnapshot -> ReminderState.RESCHEDULED
    completed -> ReminderState.COMPLETED
    !active -> ReminderState.INACTIVE
    dismissedAt != null -> ReminderState.DISMISSED
    snoozedUntil != null && snoozedUntil > now -> ReminderState.SNOOZED
    snoozedUntil != null || currentDeadline <= threshold -> ReminderState.PENDING
    else -> ReminderState.UPCOMING
}
