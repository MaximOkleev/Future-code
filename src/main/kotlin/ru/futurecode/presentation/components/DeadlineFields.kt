package ru.futurecode.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

data class DeadlineInput(
    val date: String = "",
    val time: String = "",
    private val original: Instant? = null,
) {
    fun resolve(zone: ZoneId): DeadlineResolution {
        val parsedDate = parseDate(date.trim())
        val parsedTime = parseTime(time.trim())
        if (parsedDate == null || parsedTime == null) {
            return DeadlineResolution.Invalid(
                dateError = if (parsedDate == null) "Введите дату в формате ДД.ММ.ГГГГ" else null,
                timeError = if (parsedTime == null) "Введите время в формате ЧЧ:ММ" else null,
            )
        }

        if (original != null) {
            val originalLocal = original.atZone(zone)
            if (parsedDate == originalLocal.toLocalDate() &&
                parsedTime == originalLocal.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
            ) {
                return DeadlineResolution.Valid(original)
            }
        }

        val local = parsedDate.atTime(parsedTime)
        val offsets = zone.rules.getValidOffsets(local)
        return when (offsets.size) {
            0 -> DeadlineResolution.Invalid(timeError = "Это время пропущено при переводе часов. Выберите другое.")
            1 -> DeadlineResolution.Valid(local.toInstant(offsets.single()))
            else -> DeadlineResolution.Invalid(timeError = "Это время повторяется при переводе часов. Выберите другое.")
        }
    }

    companion object {
        fun from(deadline: Instant, zone: ZoneId): DeadlineInput {
            val local = deadline.atZone(zone)
            return DeadlineInput(dateFormat.format(local), timeFormat.format(local), deadline)
        }
    }
}

sealed interface DeadlineResolution {
    data class Valid(val deadline: Instant) : DeadlineResolution
    data class Invalid(val dateError: String? = null, val timeError: String? = null) : DeadlineResolution
}

fun formatDeadline(deadline: Instant, zone: ZoneId): String {
    val local = DeadlineInput.from(deadline, zone)
    return "${local.date} ${local.time}"
}

@Composable
fun DeadlineFields(
    input: DeadlineInput,
    onInputChange: (DeadlineInput) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    errors: DeadlineResolution.Invalid? = null,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FormField(
            value = input.date,
            onValueChange = { onInputChange(input.copy(date = it)) },
            label = "Дата срока",
            modifier = Modifier.weight(1.15f),
            error = errors?.dateError,
            enabled = enabled,
            hint = "ДД.ММ.ГГГГ",
        )
        FormField(
            value = input.time,
            onValueChange = { onInputChange(input.copy(time = it)) },
            label = "Время срока",
            modifier = Modifier.weight(1f),
            error = errors?.timeError,
            enabled = enabled,
            hint = "ЧЧ:ММ",
        )
    }
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text, dateFormat).takeIf { it.year in 1..9999 }
} catch (_: DateTimeParseException) {
    null
}

private fun parseTime(text: String): LocalTime? = try {
    LocalTime.parse(text, timeFormat)
} catch (_: DateTimeParseException) {
    null
}
