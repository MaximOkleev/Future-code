package ru.futurecode.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

import ru.futurecode.domain.model.formatStoredDeadline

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

fun formatDeadline(deadline: Instant, zone: ZoneId): String = formatStoredDeadline(deadline, zone)

@Composable
@Suppress("FunctionName")
fun DeadlineFields(
    input: DeadlineInput,
    onInputChange: (DeadlineInput) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    errors: DeadlineResolution.Invalid? = null,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    var dateOpen by remember { mutableStateOf(false) }
    var timeOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1.15f)) {
                FormField(
                    value = input.date,
                    onValueChange = { onInputChange(input.copy(date = it)) },
                    label = "Дата срока",
                    modifier = Modifier.fillMaxWidth(),
                    error = errors?.dateError,
                    enabled = enabled,
                    hint = "ДД.ММ.ГГГГ",
                )
                TextButton(onClick = { dateOpen = true }, enabled = enabled) {
                    Text("Выбрать дату")
                }
            }
            Column(Modifier.weight(1f)) {
                FormField(
                    value = input.time,
                    onValueChange = { onInputChange(input.copy(time = it)) },
                    label = "Время срока",
                    modifier = Modifier.fillMaxWidth(),
                    error = errors?.timeError,
                    enabled = enabled,
                    hint = "ЧЧ:ММ",
                )
                TextButton(onClick = { timeOpen = true }, enabled = enabled) {
                    Text("Выбрать время")
                }
            }
        }
        Text("Можно выбрать срок или ввести его вручную (с точностью до минуты).", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        val resolved = input.resolve(zone)
        if (resolved is DeadlineResolution.Valid) {
            val exact = formatDeadline(resolved.deadline, zone)
            if (exact != "${input.date.trim()} ${input.time.trim()}") {
                Text("Сохранённый точный срок: $exact. При изменении даты или времени используется точность до минуты.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
    if (dateOpen && enabled) {
        DeadlineDateDialog(
            initial = parseDate(input.date.trim()) ?: LocalDate.now(zone),
            today = LocalDate.now(zone),
            onDismiss = { dateOpen = false },
            onSelect = { date ->
                onInputChange(input.copy(date = dateFormat.format(date)))
                dateOpen = false
            },
        )
    }
    if (timeOpen && enabled) {
        DeadlineTimeDialog(
            initial = parseTime(input.time.trim()) ?: LocalTime.of(18, 0),
            onDismiss = { timeOpen = false },
            onSelect = { time ->
                onInputChange(input.copy(time = timeFormat.format(time)))
                timeOpen = false
            },
        )
    }
}

@Composable
@Suppress("FunctionName")
private fun DeadlineDateDialog(initial: LocalDate, today: LocalDate, onDismiss: () -> Unit, onSelect: (LocalDate) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var picked by remember { mutableStateOf(initial) }
    var month by remember { mutableStateOf(YearMonth.from(initial)) }
    val monthFormat = remember { DateTimeFormatter.ofPattern("LLLL uuuu", Locale.forLanguageTag("ru-RU")) }
    val firstMonth = YearMonth.of(1, 1)
    val lastMonth = YearMonth.of(9999, 12)
    fun jump(date: LocalDate) {
        picked = date
        month = YearMonth.from(date)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainer,
        title = { Text("Выбор даты", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    MonthArrow("«", "Предыдущий год", month.year > 1) { month = month.minusYears(1) }
                    MonthArrow("‹", "Предыдущий месяц", month > firstMonth) { month = month.minusMonths(1) }
                    Text(monthFormat.format(month).replaceFirstChar(Char::titlecase), Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                    MonthArrow("›", "Следующий месяц", month < lastMonth) { month = month.plusMonths(1) }
                    MonthArrow("»", "Следующий год", month.year < 9999) { month = month.plusYears(1) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { day ->
                        Text(day, Modifier.weight(1f), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                }
                val offset = month.atDay(1).dayOfWeek.value - 1
                repeat(6) { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(7) { weekday ->
                            val day = week * 7 + weekday - offset + 1
                            if (day in 1..month.lengthOfMonth()) {
                                val date = month.atDay(day)
                                val chosen = date == picked
                                Surface(
                                    onClick = { picked = date },
                                    modifier = Modifier.weight(1f).height(32.dp).semantics {
                                        contentDescription = dateFormat.format(date)
                                        selected = chosen
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    color = if (chosen) colors.primaryContainer else colors.surfaceContainerLow,
                                    contentColor = if (chosen) colors.onPrimaryContainer else colors.onSurface,
                                    border = if (date == today) BorderStroke(1.dp, colors.primary) else null,
                                ) {
                                    Box(contentAlignment = Alignment.Center) { Text(day.toString(), style = MaterialTheme.typography.bodyMedium) }
                                }
                            } else {
                                Box(Modifier.weight(1f).height(32.dp))
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { jump(today) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp)) { Text("Сегодня") }
                    TextButton(onClick = { jump(today.plusDays(1)) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp)) { Text("Завтра") }
                    TextButton(onClick = { jump(today.plusWeeks(1)) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp)) { Text("+7 дней") }
                }
                Text("Выбрано: ${dateFormat.format(picked)}", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
        },
        confirmButton = { Button(onClick = { onSelect(picked) }) { Text("Выбрать") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
@Suppress("FunctionName")
private fun MonthArrow(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp).semantics { contentDescription = description }) {
        Text(label, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
@Suppress("FunctionName")
private fun DeadlineTimeDialog(initial: LocalTime, onDismiss: () -> Unit, onSelect: (LocalTime) -> Unit) {
    var hour by remember { mutableStateOf(initial.hour) }
    var minute by remember { mutableStateOf(initial.minute) }
    val colors = MaterialTheme.colorScheme
    val current = LocalTime.of(hour, minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceContainer,
        title = { Text("Выбор времени", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(timeFormat.format(current), Modifier.fillMaxWidth(), color = colors.primary, textAlign = TextAlign.Center, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectField("Часы", (0..23).toList(), hour, { hour = it }, { it.toString().padStart(2, '0') }, Modifier.weight(1f))
                    SelectField("Минуты", (0..59).toList(), minute, { minute = it }, { it.toString().padStart(2, '0') }, Modifier.weight(1f))
                }
                Text("Быстрый выбор", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(9, 12, 18).forEach { value ->
                        OutlinedButton(onClick = { hour = value; minute = 0 }, modifier = Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp)) {
                            Text("${value.toString().padStart(2, '0')}:00")
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSelect(current) }) { Text("Выбрать") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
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
