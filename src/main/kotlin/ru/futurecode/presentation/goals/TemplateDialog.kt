package ru.futurecode.presentation.goals

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import ru.futurecode.domain.service.deadlinePrecision
import ru.futurecode.domain.service.GoalTemplate
import ru.futurecode.domain.service.goalTemplates
import ru.futurecode.domain.service.Outcome
import ru.futurecode.domain.service.previewTemplate
import ru.futurecode.presentation.components.*

@Composable
@Suppress("FunctionName")
internal fun TemplateDialog(clock: Clock, busy: Boolean, error: String?, onDismiss: () -> Unit, onCreate: (GoalTemplate, String, Instant) -> Unit) {
    var template by remember { mutableStateOf(goalTemplates.first()) }
    var name by remember { mutableStateOf(template.title) }
    var input by remember { mutableStateOf(DeadlineInput.from(clock.instant().plus(14, ChronoUnit.DAYS).deadlinePrecision(clock.zone), clock.zone)) }
    var attempted by remember { mutableStateOf(false) }
    val result = input.resolve(clock.zone)
    val preview = if (result is DeadlineResolution.Valid) previewTemplate(template, result.deadline, clock) else null
    FormDialog("Цель из шаблона", onDismiss, {
        attempted = true
        if (name.isNotBlank() && result is DeadlineResolution.Valid && preview is Outcome.Success) onCreate(template, name, result.deadline)
    }, confirmLabel = "Создать цель", isSaving = busy, error = error) {
        SelectField("Шаблон", goalTemplates, template, { template = it; name = it.title }, { it.title }, Modifier.fillMaxWidth(), !busy)
        FormField(name, { name = it }, "Название", Modifier.fillMaxWidth(), error = if (attempted && name.isBlank()) "Введите название." else null, enabled = !busy)
        Text(template.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Этапы (${template.stages.size})", style = MaterialTheme.typography.titleSmall)
        DeadlineFields(input, { input = it }, enabled = !busy, errors = if (attempted) result as? DeadlineResolution.Invalid else null, zone = clock.zone)
        when (preview) {
            is Outcome.Success -> preview.value.forEachIndexed { index, draft ->
                Text("${index + 1}. ${draft.title}", style = MaterialTheme.typography.bodyMedium)
                Text(formatDeadline(draft.deadline, clock.zone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is Outcome.Failure -> Text(preview.message, color = MaterialTheme.colorScheme.error)
            null -> Text("Введите корректный срок, чтобы увидеть даты этапов.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("После создания сроки можно изменить.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
