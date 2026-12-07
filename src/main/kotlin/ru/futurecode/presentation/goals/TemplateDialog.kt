package ru.futurecode.presentation.goals

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import ru.futurecode.domain.service.GoalTemplate
import ru.futurecode.domain.service.goalTemplates
import ru.futurecode.presentation.components.*

@Composable
internal fun TemplateDialog(clock: Clock, busy: Boolean, error: String?, onDismiss: () -> Unit, onCreate: (GoalTemplate, String, Instant) -> Unit) {
    var template by remember { mutableStateOf(goalTemplates.first()) }
    var name by remember { mutableStateOf(template.title) }
    var input by remember { mutableStateOf(DeadlineInput.from(clock.instant().plus(14, ChronoUnit.DAYS), clock.zone)) }
    var attempted by remember { mutableStateOf(false) }
    val result = input.resolve(clock.zone)
    FormDialog("Цель из шаблона", onDismiss, {
        attempted = true
        if (name.isNotBlank() && result is DeadlineResolution.Valid) onCreate(template, name, result.deadline)
    }, confirmLabel = "Создать цель", isSaving = busy, error = error) {
        SelectField("Шаблон", goalTemplates, template, { template = it; name = it.title }, { it.title }, Modifier.fillMaxWidth(), !busy)
        FormField(name, { name = it }, "Название", Modifier.fillMaxWidth(), error = if (attempted && name.isBlank()) "Введите название." else null, enabled = !busy)
        Text(template.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Этапы (${template.stages.size})", style = MaterialTheme.typography.titleSmall)
        template.stages.forEachIndexed { index, stage -> Text("${index + 1}. $stage", style = MaterialTheme.typography.bodySmall) }
        Text("Этапы распределяются по дням перед выбранным сроком. После создания их можно изменить.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        DeadlineFields(input, { input = it }, enabled = !busy, errors = if (attempted) result as? DeadlineResolution.Invalid else null, zone = clock.zone)
    }
}
