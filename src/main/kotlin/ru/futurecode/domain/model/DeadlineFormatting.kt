package ru.futurecode.domain.model

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val deadlineDate = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
private val deadlineMinutes = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val deadlineSeconds = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)
private val deadlineMillis = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.ROOT)

internal fun formatDeadlineTime(deadline: Instant, zone: ZoneId): String = formatTime(deadline.atZone(zone))

internal fun formatStoredDeadline(deadline: Instant, zone: ZoneId): String {
    val local = deadline.atZone(zone)
    return "${deadlineDate.format(local)} ${formatTime(local)}"
}

private fun formatTime(local: ZonedDateTime): String {
    val formatter = when {
        local.nano != 0 -> deadlineMillis
        local.second != 0 -> deadlineSeconds
        else -> deadlineMinutes
    }
    val offset = if (local.zone.rules.getValidOffsets(local.toLocalDateTime()).size > 1) " ${local.offset}" else ""
    return "${formatter.format(local)}$offset"
}
